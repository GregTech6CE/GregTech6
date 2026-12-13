package gregtech.api.addon.material;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.api.material.view.MaterialCatalogView;
import gregtech.api.material.view.MaterialTagsView;
import gregtech.api.material.view.MaterialView;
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
    void unsupportedCatalogFailsExplicitly() {
        MaterialCatalogView catalog = new MaterialCatalogView() {
            @Override
            public long revision() {
                return 0;
            }

            @Override
            public Optional<MaterialKey> resolve(String name) {
                return Optional.empty();
            }

            @Override
            public MaterialTagsView tags() {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<MaterialView> find(MaterialKey key) {
                return Optional.empty();
            }

            @Override
            public List<MaterialView> materials() {
                return List.of();
            }
        };

        assertThrows(UnsupportedOperationException.class, catalog::specialProcesses);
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
