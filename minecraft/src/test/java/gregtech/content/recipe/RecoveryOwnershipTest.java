package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ItemMaterialForms#compositionTagForm}. */
class RecoveryOwnershipTest {
    @Test
    void compositionTagFormIgnoresNonCompositionFormsAndRejectsAmbiguity() {
        var ore = new ItemMaterialForm("ore", "Tin");
        var raw = new ItemMaterialForm("oreRaw", "Tin");
        assertEquals(ore, ItemMaterialForms.compositionTagForm(List.of(raw, ore)));
        assertNull(ItemMaterialForms.compositionTagForm(List.of(raw)));
        assertNull(ItemMaterialForms.compositionTagForm(List.of(ore, new ItemMaterialForm("ingot", "Tin"))));
    }
}
