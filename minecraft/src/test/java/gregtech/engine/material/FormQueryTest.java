package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.form.FormIndex;
import gregtech.testcompat.TestGameCompat;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

class FormQueryTest {
    @Test
    void theLedgerChangesAdmissionButNeverIdentifiesTheStack() {
        TestGameCompat.bootstrapRegistries();
        MaterialPrefixes.bootstrap();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);
        var other = new GTMaterial(2, "Copper", "Copper", 0xFFFFFF);
        var identity = FormIdentity.item(MaterialPrefix.ingot, iron);
        for (var item : java.util.List.of(Items.IRON_INGOT, Items.IRON_BLOCK, Items.PAPER, Items.STICK)) {
            var stack = new ItemStack(item);
            var index = new FormIndex(
                    Map.of(item, new FormIndex.Binding(ItemMaterialForms.Origin.EXPLICIT, identity, null)),
                    Map.of(),
                    Map.of());
            try (var ledger = mockStatic(ItemMaterialRegistry.class);
                    var forms = mockStatic(ItemMaterialForms.class)) {
                assertSame(identity, index.formOf(stack));
                assertSame(identity, index.usableFormOf(stack));
                ledger.verifyNoInteractions();
                forms.when(() -> ItemMaterialForms.usableFormOf(stack))
                        .thenAnswer(ignored -> index.usableFormOf(stack));
                for (var data : java.util.List.of(
                        Optional.<ItemComposition>empty(),
                        Optional.of(new ItemComposition(iron, 2 * GTValues.U)),
                        Optional.of(new ItemComposition(other, GTValues.U)),
                        Optional.of(new ItemComposition(iron, GTValues.U)))) {
                    ledger.when(() -> ItemMaterialRegistry.get(stack)).thenReturn(data);
                    assertSame(identity, index.usableFormOf(stack));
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
