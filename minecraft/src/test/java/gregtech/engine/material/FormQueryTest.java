package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.form.FormIndex;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

class FormQueryTest {
    @Test
    void theLedgerChangesAdmissionButNeverIdentifiesTheStack() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);
        var other = new GTMaterial(2, "Copper", "Copper", 0xFFFFFF);
        var identity = FormIdentity.item(MaterialPrefix.ingot, iron);
        var carriers = Map.of(
                Items.PAPER, ItemMaterialForms.Origin.NATIVE,
                Items.IRON_BLOCK, ItemMaterialForms.Origin.NATIVE,
                Items.IRON_INGOT, ItemMaterialForms.Origin.UNIFICATION,
                Items.STICK, ItemMaterialForms.Origin.ADDON);
        for (var item : carriers.keySet()) {
            var stack = new ItemStack(item);
            var index = new FormIndex(
                    Map.of(item, new FormIndex.Binding(carriers.get(item), identity, null)), Map.of(), Map.of());
            try (var ledger = mockStatic(ItemMaterialRegistry.class);
                    var generation = mockStatic(MaterialGeneration.class)) {
                generation.when(() -> MaterialGeneration.forms(any())).thenReturn(index);
                assertSame(identity, ItemMaterialForms.formOf(stack));
                assertSame(identity, ItemMaterialForms.usableFormOf(stack));
                ledger.verifyNoInteractions();
                for (var data : java.util.List.of(
                        Optional.<ItemComposition>empty(),
                        Optional.of(new ItemComposition(iron, 2 * GTValues.U)),
                        Optional.of(new ItemComposition(other, GTValues.U)),
                        Optional.of(new ItemComposition(iron, GTValues.U)))) {
                    ledger.when(() -> ItemMaterialRegistry.get(stack)).thenReturn(data);
                    assertSame(identity, ItemMaterialForms.usableFormOf(stack));
                    assertEquals(
                            data.isPresent()
                                    && data.get().material() == iron
                                    && data.get().amount() == GTValues.U,
                            MaterialEquivalence.admitsProcessing(stack, identity.key(), GTValues.U));
                }
            }
        }
    }
}
