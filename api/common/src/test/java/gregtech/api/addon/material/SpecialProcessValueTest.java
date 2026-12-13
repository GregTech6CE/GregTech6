package gregtech.api.addon.material;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcesses;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class SpecialProcessValueTest {
    @Test
    void methodDerivesStableMaterialTags() {
        var method = new SpecialProcessMethod(
                MaterialProcessKey.multiple(
                        new DataKey("example", "special_process/wash"), SpecialProcessValue.class),
                "gt.recipe.bath",
                "example.special_process.wash");

        assertEquals(new DataKey("example", "special_process/wash/target"), method.targetTag());
        assertEquals(new DataKey("example", "special_process/wash/reagent"), method.reagentTag());
    }

    @Test
    void targetRejectsIncompleteRecipePlans() {
        var output = new SpecialProcessValue.ItemOutput(
                new MaterialKey("Iron"),
                List.of(new SpecialProcessValue.FormCount(new FormKey("dust"), 1)),
                10_000);

        assertThrows(
                IllegalArgumentException.class,
                () -> new SpecialProcessValue.Target(
                        Map.of(), List.of(output), List.of(), 1, 1, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new SpecialProcessValue.Target(
                        Map.of(new FormKey("dust"), 1), List.of(), List.of(), 1, 1, 0));
    }

    @Test
    void fluidOutputUsesOneAmountAndPreservesPhaseOrder() {
        var water = new MaterialKey("Water");
        var liquid = new FormKey("liquid");
        var gas = new FormKey("gas");
        var output = new SpecialProcessValue.FluidOutput(water, 250, List.of(liquid, gas));
        assertEquals(List.of(liquid, gas), output.phases());
        assertEquals(250, output.millibuckets());
        assertThrows(IllegalArgumentException.class,
                () -> new SpecialProcessValue.FluidOutput(water, 250, List.of()));
    }

    @Test
    void specialMethodsAreIndexedByIdAndPreserveOrder() {
        var method = SpecialProcessMethod.builder("example", "wash")
                .recipeMap("gt.recipe.bath").displayNameKey("example.wash").build();
        var processes = new MaterialProcesses(Map.of(), List.of(method));
        assertEquals(List.of(method), processes.methods());
        assertEquals(Optional.of(method), processes.method(method.process().id()));
        assertEquals(Optional.empty(), processes.method(new DataKey("example", "missing")));
        assertThrows(UnsupportedOperationException.class, () -> processes.methods().clear());
    }

    @Test
    void targetBuilderDerivesFormsAndFreezesQuantities() {
        var method = SpecialProcessMethod.builder("example", "wash")
                .recipeMap("gt.recipe.bath").displayNameKey("example.wash").build();
        var dust = new FormKey("dust");
        var builder = SpecialProcessValue.Target.builder()
                .input(dust, 2).item(new MaterialKey("Iron"), dust, 1)
                .reagentAmount(100).duration(20).euPerTick(4);
        var target = builder.build();
        var rule = target.rule();
        builder.input(new FormKey("ingot"), 3);
        assertEquals(java.util.Set.of(dust), rule.forms());
        assertEquals(Map.of(dust, 2), target.inputCounts());
        assertEquals(target, method.process().type().cast(rule.value()));
        assertThrows(IllegalArgumentException.class, () -> builder.input(dust, 1));
    }

    @Test
    void invalidInputsAndOutputsFailBeforeBuild() {
        var builder = SpecialProcessValue.Target.builder();
        var iron = new MaterialKey("Iron");
        var dust = new FormKey("dust");
        assertEquals("input form", assertThrows(NullPointerException.class, () -> builder.input(null, 1)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> builder.input(dust, 0));
        assertEquals("item output", assertThrows(NullPointerException.class, () -> builder.item(null)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> builder.fluid(iron, 10, (FormKey) null));
        var target = builder.input(dust, 1).item(iron, dust, 1).duration(1).reagentAmount(1).build();
        assertEquals(Map.of(dust, 1), target.inputCounts());
        assertEquals(1, target.itemOutputs().size());
        assertEquals(List.of(), target.fluidOutputs());
    }

    @Test
    void directConstructionIdentifiesMissingElements() {
        var error = assertThrows(IllegalArgumentException.class, () -> new SpecialProcessValue.Target(
                Map.of(new FormKey("dust"), 1), java.util.Collections.singletonList(null), List.of(), 1, 1, 0));
        assertEquals("Null entry in itemOutputs", error.getMessage());
    }
}
