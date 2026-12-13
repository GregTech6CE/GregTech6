package gregtech.api.addon.material;

import gregtech.api.material.DataKey;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.MaterialDecompositionRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialProcesses;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.PropertyKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaterialTest {
    @Test
    void typedMetadataRejectsTypeConflictsAndMutableValues() {
        var id = new DataKey("test_addon", "hardness");
        var hardness = new PropertyKey<>(id, Integer.class);
        var builder = MaterialMetadata.builder().property(hardness, 3).flag(new DataKey("test_addon", "tough"));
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
        var includes = new java.util.HashSet<DataKey>();
        includes.add(leaf);
        var tag = new MaterialTagDeclaration(parent, includes);
        includes.clear();
        assertEquals(Set.of(leaf), tag.includes());
        assertThrows(UnsupportedOperationException.class, () -> tag.includes().clear());

        var groupKey = new MaterialGroupKey(new DataKey("test_addon", "family"));
        var materials = new java.util.HashSet<MaterialKey>();
        materials.add(new MaterialKey("Iron"));
        var group = new MaterialGroupDeclaration(groupKey, "Family", materials, Set.of());
        materials.clear();
        assertEquals(Set.of(new MaterialKey("Iron")), group.materials());
        assertThrows(
                UnsupportedOperationException.class, () -> group.materials().clear());
    }

    @Test
    void processDeclarationsAreTypedAndImmutable() {
        var process = MaterialProcessKey.multiple(new DataKey("test_addon", "throw_into_water"), String.class);
        var forms = new java.util.HashSet<FormKey>();
        forms.add(new FormKey("dust"));
        var declaration = new MaterialProcessDeclaration<>("Iron", process, forms, "swim");
        forms.clear();
        assertEquals(Set.of(new FormKey("dust")), declaration.forms());
        assertThrows(
                UnsupportedOperationException.class, () -> declaration.forms().clear());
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
        var routes = new java.util.HashSet<MaterialDecompositionRule.Route>();
        routes.add(MaterialDecompositionRule.Route.CENTRIFUGE);
        var rule = new MaterialDecompositionRule(routes, java.util.List.of(fluid), true);
        routes.clear();
        assertEquals(Set.of(MaterialDecompositionRule.Route.CENTRIFUGE), rule.routes());
        assertThrows(UnsupportedOperationException.class, () -> rule.routes().clear());
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDecompositionRule(
                        Set.of(MaterialDecompositionRule.Route.CENTRIFUGE), java.util.List.of(fluid, fluid), false));
        assertEquals(MaterialDecompositionRule.class, MaterialProcessKeys.DECOMPOSITION.type());
    }

    @Test
    void processViewSupportsFormSpecificQueries() {
        var iron = new MaterialKey("Iron");
        var dust = new FormKey("dust");
        var process = MaterialProcessKey.multiple(new DataKey("test_addon", "throw_into_water"), String.class);
        var rule = new MaterialProcessRule<>(Set.of(dust), "wet");
        var material = iron(Map.of(process, List.of(rule)));
        var view = new MaterialProcesses(Map.of(iron, material), List.of());
        assertEquals("wet", view.find(iron, dust, process).get(0).value());
        assertTrue(view.find(iron, new FormKey("ingot"), process).isEmpty());
        assertTrue(view.supports(iron, process));
    }

    @Test
    void processViewDistinguishesSingleAndMultipleRules() {
        var iron = new MaterialKey("Iron");
        var single = MaterialProcessKey.single(new DataKey("test_addon", "single"), String.class);
        var multiple = MaterialProcessKey.multiple(new DataKey("test_addon", "multiple"), String.class);
        var singleRule = new MaterialProcessRule<>(Set.of(), "one");
        var first = new MaterialProcessRule<>(Set.of(), "first");
        var second = new MaterialProcessRule<>(Set.of(), "second");
        var material = iron(Map.of(single, List.of(singleRule), multiple, List.of(first, second)));
        var view = new MaterialProcesses(Map.of(iron, material), List.of());
        assertEquals("one", material.process(single).orElseThrow().value());
        assertTrue(material.process(multiple).isEmpty());
        assertEquals(List.of(first, second), material.processes(multiple));
        assertTrue(view.find(new MaterialKey("Unknown"), single).isEmpty());
        assertEquals("one", view.findSingle(iron, single).orElseThrow().value());
        assertTrue(view.findSingle(iron, multiple).isEmpty());
        assertEquals(2, view.find(iron, multiple).size());
    }

    private static Material iron(Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> rules) {
        return new Material(new MaterialKey("Iron"), new MaterialInfo(1, "iron", "Iron", 123, "gt6ce"),
                MaterialMetadata.builder().build(), Set.of(), Set.of(), rules);
    }

    @Test
    void capturesProcessListsAndChecksValueTypes() {
        var process = MaterialProcessKey.multiple(new DataKey("test", "wash"), String.class);
        var rules = new ArrayList<MaterialProcessRule<?>>();
        rules.add(MaterialProcessRule.anyForm("first"));
        var material = iron(Map.of(process, rules));
        rules.clear();
        assertEquals("first", material.processes(process).get(0).value());
        assertThrows(UnsupportedOperationException.class, () -> material.processes(process).clear());
        assertThrows(UnsupportedOperationException.class, () -> material.processKeys().clear());
        assertThrows(ClassCastException.class, () -> iron(Map.of(process, List.of(MaterialProcessRule.anyForm(1)))));
    }

    @Test
    void capturesResolvedTagsAndSeparatesItemFormsFromAllRules() {
        var tag = new DataKey("example", "metal");
        var tags = new java.util.HashSet<>(Set.of(tag));
        var dust = new FormKey("dust");
        var block = new FormKey("block");
        var rules = Set.of(new MaterialFormRule(dust, MaterialFormKind.ITEM, 1, false, "test"),
                new MaterialFormRule(block, MaterialFormKind.BLOCK, 9, false, "test"));
        var material = new Material(new MaterialKey("Iron"), new MaterialInfo(1, "iron", "Iron", 123, "gt6ce"),
                MaterialMetadata.builder().build(), tags, rules, Map.of());
        tags.clear();
        assertTrue(material.hasTag(tag));
        assertTrue(material.hasForm(dust));
        assertFalse(material.hasForm(block));
        assertEquals(rules, material.formRules());
        assertThrows(UnsupportedOperationException.class, () -> material.forms().clear());
        assertThrows(UnsupportedOperationException.class, () -> material.tags().clear());
    }
}
