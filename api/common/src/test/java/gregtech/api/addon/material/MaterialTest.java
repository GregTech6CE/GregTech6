package gregtech.api.addon.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.internal.material.MaterialProcessRules;
import gregtech.api.internal.material.PublishedMaterial;
import gregtech.api.material.DataKey;
import gregtech.api.material.GTValues;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.group.MaterialGroup;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.MaterialDecompositionRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.MaterialProperties;
import gregtech.api.material.property.PropertyKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MaterialTest {
    @Test
    void typedMetadataRejectsTypeConflictsAndMutableValues() {
        var id = new DataKey("test_addon", "hardness");
        var hardness = new PropertyKey<>(id, Integer.class);
        var metalTag = new DataKey("test_addon", "metal_description");
        var builder = MaterialMetadata.builder()
                .property(hardness, 3)
                .property(MaterialProperties.DENSITY, 7.874F)
                .flag(new DataKey("test_addon", "tough"))
                .tag(metalTag);
        assertThrows(IllegalArgumentException.class, () -> builder.property(new PropertyKey<>(id, String.class), "3"));
        assertThrows(
                IllegalArgumentException.class,
                () -> MaterialMetadata.builder()
                        .property(
                                new PropertyKey<>(new DataKey("test_addon", "mutable"), ArrayList.class),
                                new ArrayList<>()));
        var snapshot = builder.build();
        builder.flag(new DataKey("test_addon", "later"));
        assertEquals(1, snapshot.flags().size());
        assertEquals(Set.of(metalTag), snapshot.tags());
        assertEquals(7.874F, snapshot.property(MaterialProperties.DENSITY).orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.flags().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.keys().clear());
        assertThrows(IllegalArgumentException.class, () -> snapshot.property(new PropertyKey<>(id, String.class)));
        assertEquals(3, snapshot.property(hardness).orElseThrow());
        assertTrue(snapshot.property(new PropertyKey<>(new DataKey("test_addon", "unknown"), Long.class))
                .isEmpty());
    }

    @Test
    void keysValidateWithoutSilentlyChangingIdentity() {
        assertEquals("Iron", new MaterialKey("Iron").name());
        assertThrows(IllegalArgumentException.class, () -> new MaterialKey(" Iron"));
        assertThrows(IllegalArgumentException.class, () -> new MaterialKey("Iron Alloy"));
        assertThrows(IllegalArgumentException.class, () -> new FormKey(""));
        assertThrows(IllegalArgumentException.class, () -> new DataKey("UpperCase", "value"));
        assertThrows(IllegalArgumentException.class, () -> new MaterialInfo(-1, "group", "group", 0, "gt6ce"));
        assertTrue(MaterialProcessKeys.legacyTarget(null).isEmpty());
        assertTrue(MaterialProcessKeys.legacyTargetName(null).isEmpty());
    }

    @Test
    void tagAndGroupDeclarationsCopyMutableInputs() {
        var leaf = new DataKey("test_addon", "leaf");
        var parent = new DataKey("test_addon", "parent");
        var includes = new HashSet<DataKey>();
        includes.add(leaf);
        var tag = new MaterialTagDeclaration(parent, includes);
        includes.clear();
        assertEquals(Set.of(leaf), tag.includes());
        assertThrows(UnsupportedOperationException.class, () -> tag.includes().clear());

        var groupKey = new MaterialGroupKey(new DataKey("test_addon", "family"));
        var ironKey = new MaterialKey("Iron");
        var materials = new HashSet<MaterialKey>();
        materials.add(ironKey);
        var group = new MaterialGroupDeclaration(groupKey, "Family", materials, Set.of());
        materials.clear();
        assertEquals(Set.of(ironKey), group.materials());
        assertThrows(UnsupportedOperationException.class, () -> group.materials().clear());

        var publishedGroup = new MaterialGroup(groupKey, "Family", Set.of(ironKey));
        assertTrue(publishedGroup.members().contains(ironKey));
    }

    @Test
    void processDeclarationsAreTypedAndImmutable() {
        var process = MaterialProcessKey.multiple(new DataKey("test_addon", "throw_into_water"), String.class);
        var forms = new HashSet<FormKey>();
        forms.add(new FormKey("dust"));
        var declaration = new MaterialProcessDeclaration<>("Iron", process, forms, "swim");
        forms.clear();
        assertEquals(Set.of(new FormKey("dust")), declaration.forms());
        assertThrows(UnsupportedOperationException.class, () -> declaration.forms().clear());
        @SuppressWarnings("rawtypes")
        MaterialProcessKey integerProcess =
                MaterialProcessKey.multiple(new DataKey("test_addon", "throw_into_water"), Integer.class);
        @SuppressWarnings("unchecked")
        var invalid = assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialProcessDeclaration("Iron", integerProcess, Set.of(), "wrong"));
        assertTrue(invalid.getMessage().contains("type mismatch"));
    }

    @Test
    void decompositionRulesRetainNativeQuantitiesAndRejectDuplicatePhases() {
        var fluid = new MaterialDecompositionRule.FluidBinding(
                MaterialDecompositionRule.Phase.LIQUID, "molten.iron", 648648000L, 144);
        var routes = new HashSet<MaterialDecompositionRule.Route>();
        routes.add(MaterialDecompositionRule.Route.CENTRIFUGE);
        var rule = new MaterialDecompositionRule(routes, List.of(fluid), true);
        routes.clear();
        assertEquals(Set.of(MaterialDecompositionRule.Route.CENTRIFUGE), rule.routes());
        assertThrows(UnsupportedOperationException.class, () -> rule.routes().clear());
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDecompositionRule(
                        Set.of(MaterialDecompositionRule.Route.CENTRIFUGE), List.of(fluid, fluid), false));
        assertEquals(MaterialDecompositionRule.class, MaterialProcessKeys.DECOMPOSITION.type());
    }

    @Test
    void materialFiltersProcessRulesByInputForm() {
        var dust = new FormKey("dust");
        var process = MaterialProcessKey.multiple(new DataKey("test_addon", "throw_into_water"), String.class);
        var rule = new MaterialProcessRule<>(Set.of(dust), "wet");
        var material = iron(Map.of(process, List.of(rule)));
        assertEquals("wet", material.processes(process, dust).get(0).value());
        assertTrue(material.processes(process, new FormKey("ingot")).isEmpty());
        assertTrue(material.processKeys().contains(process));
        var general = MaterialProcessRule.anyForm("all");
        var combined = iron(Map.of(process, List.of(general, rule)));
        assertEquals(List.of(general, rule), combined.processes(process, dust));
        assertEquals(List.of(general), combined.processes(process, new FormKey("ingot")));
    }

    @Test
    void materialDistinguishesSingleAndMultipleRules() {
        var single = MaterialProcessKey.single(new DataKey("test_addon", "single"), String.class);
        var multiple = MaterialProcessKey.multiple(new DataKey("test_addon", "multiple"), String.class);
        var singleRule = new MaterialProcessRule<>(Set.of(), "one");
        var first = new MaterialProcessRule<>(Set.of(), "first");
        var second = new MaterialProcessRule<>(Set.of(), "second");
        var material = iron(Map.of(single, List.of(singleRule), multiple, List.of(first, second)));
        assertEquals("one", material.process(single).orElseThrow().value());
        assertTrue(material.process(multiple).isEmpty());
        assertEquals(List.of(first, second), material.processes(multiple));
        var missing = MaterialProcessKey.single(new DataKey("test_addon", "missing"), String.class);
        assertTrue(material.process(missing).isEmpty());
        assertTrue(material.processes(missing).isEmpty());
    }

    @Test
    void publishedMaterialsCompareByValue() {
        var material = iron(Map.of());
        var another = iron(Map.of());
        assertEquals(material, another);
        assertEquals(material.hashCode(), another.hashCode());
        assertTrue(material.toString().contains("Iron"));
    }

    private static Material iron(Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> rules) {
        var dust = new MaterialFormRule(new FormKey("dust"), MaterialFormKind.ITEM, GTValues.U, false, "test");
        return new PublishedMaterial(
                new MaterialKey("Iron"),
                new MaterialInfo(1, "iron", "Iron", 123, "gt6ce"),
                MaterialMetadata.builder().build(),
                Set.of(),
                Set.of(dust),
                new MaterialProcessRules(rules));
    }

    @Test
    void capturesProcessListsAndChecksValueTypes() {
        var process = MaterialProcessKey.multiple(new DataKey("test", "wash"), String.class);
        var rules = new ArrayList<MaterialProcessRule<?>>();
        rules.add(MaterialProcessRule.anyForm("first"));
        var material = iron(Map.of(process, rules));
        rules.clear();
        assertThrows(IllegalArgumentException.class, () -> iron(Map.of(process, List.of())));
        assertEquals("first", material.processes(process).get(0).value());
        assertThrows(UnsupportedOperationException.class, () -> material.processes(process).clear());
        assertThrows(UnsupportedOperationException.class, () -> material.processKeys().clear());
        assertThrows(
                IllegalArgumentException.class,
                () -> iron(Map.of(process, List.of(MaterialProcessRule.anyForm(1)))));
    }

    @Test
    void capturesResolvedTagsAndSeparatesItemFormsFromAllRules() {
        var tag = new DataKey("example", "metal");
        var tags = new HashSet<>(Set.of(tag));
        var dust = new FormKey("dust");
        var block = new FormKey("block");
        var rules = Set.of(
                new MaterialFormRule(dust, MaterialFormKind.ITEM, 1, false, "test"),
                new MaterialFormRule(block, MaterialFormKind.BLOCK, 9, false, "test"));
        var material = new PublishedMaterial(
                new MaterialKey("Iron"),
                new MaterialInfo(1, "iron", "Iron", 123, "gt6ce"),
                MaterialMetadata.builder().build(),
                tags,
                rules,
                MaterialProcessRules.EMPTY);
        tags.clear();
        assertTrue(material.hasTag(tag));
        assertTrue(material.hasForm(dust));
        assertFalse(material.hasForm(block));
        assertEquals(rules, material.formRules());
        assertThrows(UnsupportedOperationException.class, () -> material.forms().clear());
        assertThrows(UnsupportedOperationException.class, () -> material.tags().clear());
    }
}
