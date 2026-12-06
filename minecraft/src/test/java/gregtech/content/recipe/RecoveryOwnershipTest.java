package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Pure ownership checks for thermal recovery and composition-tag disambiguation. */
class RecoveryOwnershipTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException ignored) {
        }
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void cinnabarUsesOrdinaryThermalOwnershipWhileTitaniumDustFractionStaysExplicit() {
        var cinnabar = GTMaterialRegistry.get("Cinnabar");
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(MaterialPrefix.dust, cinnabar));
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(MaterialPrefix.crushedPurified, cinnabar));
        assertTrue(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, GTMaterialRegistry.get("Titanium")));
    }

    @Test
    void compositionTagFormIgnoresNonCompositionFormsAndRejectsAmbiguity() {
        var ore = new ItemMaterialForm("ore", "Tin");
        var raw = new ItemMaterialForm("oreRaw", "Tin");
        assertEquals(ore, ItemMaterialForms.compositionTagForm(List.of(raw, ore)));
        assertNull(ItemMaterialForms.compositionTagForm(List.of(raw)));
        assertNull(ItemMaterialForms.compositionTagForm(List.of(ore, new ItemMaterialForm("ingot", "Tin"))));
    }
}
