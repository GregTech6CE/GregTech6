package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link ThermalRecoveryOwnership} and {@link ItemMaterialForms#compositionTagForm}. */
@ExtendWith(MockitoExtension.class)
class RecoveryOwnershipTest {
    @Mock
    private Predicate<GTMaterial> isCoreMaterial;

    @Mock
    private Predicate<GTMaterial> wholeDustMetal;

    private static GTMaterial validMaterial() {
        GTMaterial material = mock(GTMaterial.class);
        when(material.isValid()).thenReturn(true);
        when(material.resolve()).thenReturn(material);
        return material;
    }

    @Test
    void reviewedSpecialOwnerAcceptsFractionDustsForCoreWholeDustMetal() {
        GTMaterial titanium = validMaterial();
        when(isCoreMaterial.test(titanium)).thenReturn(true);
        when(wholeDustMetal.test(titanium)).thenReturn(true);

        assertTrue(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, titanium, isCoreMaterial, wholeDustMetal));
        assertTrue(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustTiny, titanium, isCoreMaterial, wholeDustMetal));
        assertTrue(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustDiv72, titanium, isCoreMaterial, wholeDustMetal));
    }

    @Test
    void reviewedSpecialOwnerRejectsWholeDustAndNonWholeDustMaterials() {
        GTMaterial metal = validMaterial();
        when(isCoreMaterial.test(metal)).thenReturn(true);
        when(wholeDustMetal.test(metal)).thenReturn(true);
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dust, metal, isCoreMaterial, wholeDustMetal));

        GTMaterial mineral = validMaterial();
        when(isCoreMaterial.test(mineral)).thenReturn(true);
        when(wholeDustMetal.test(mineral)).thenReturn(false);
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, mineral, isCoreMaterial, wholeDustMetal));
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.crushedPurified, mineral, isCoreMaterial, wholeDustMetal));
    }

    @Test
    void reviewedSpecialOwnerRejectsNullInvalidAndNonCoreMaterials() {
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, null, isCoreMaterial, wholeDustMetal));
        GTMaterial invalid = mock(GTMaterial.class);
        when(invalid.isValid()).thenReturn(false);
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, invalid, isCoreMaterial, wholeDustMetal));
        verifyNoInteractions(isCoreMaterial, wholeDustMetal);

        GTMaterial addon = validMaterial();
        when(isCoreMaterial.test(addon)).thenReturn(false);
        assertFalse(ThermalRecoveryOwnership.reviewedSpecialOwner(
                MaterialPrefix.dustSmall, addon, isCoreMaterial, wholeDustMetal));
        verifyNoInteractions(wholeDustMetal);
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
