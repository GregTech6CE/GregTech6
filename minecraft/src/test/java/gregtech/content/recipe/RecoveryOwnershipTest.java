package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemFormTags;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ItemFormTags#candidates}. */
class RecoveryOwnershipTest {
    @Test
    void compositionTagFormIgnoresNonCompositionFormsAndRejectsAmbiguity() {
        MaterialPrefixes.bootstrap();
        var ore = new FormIdentity.Key("ore", "Tin");
        var raw = new FormIdentity.Key("oreRaw", "Tin");
        assertEquals(List.of(ore), ItemFormTags.candidates(List.of(raw, ore, ore)));
        assertEquals(List.of(), ItemFormTags.candidates(List.of(raw, new FormIdentity.Key("toolHeadDrill", "Tin"))));
        var ingot = new FormIdentity.Key("ingot", "Tin");
        assertEquals(List.of(ore, ingot), ItemFormTags.candidates(List.of(ore, ingot)));
    }
}
