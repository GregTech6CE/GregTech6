package gregtech.api.addon.material;

import gregtech.api.material.GTValues;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PrefixDeclarationTest {
    @Test
    void acceptsIdentifierMaterialNames() {
        PrefixDeclaration prefix = new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot",
                List.of("Iron", "CertusQuartz"), Set.of());
        assertEquals(List.of("Iron", "CertusQuartz"), prefix.materials().stream().map(gregtech.api.material.MaterialKey::name).toList());
    }

    @Test
    void keepsLongAndMultilineDisplayText() {
        String text = "A".repeat(65);
        PrefixDeclaration prefix = new PrefixDeclaration(
                "ingot", text, "\nIngot", GTValues.U, "material/ingot", List.of("Iron"), Set.of());
        assertEquals(text, prefix.displayPrefix());
        assertEquals("\nIngot", prefix.displaySuffix());
    }

    @Test
    void rejectsInvalidBlockTagAndRepeatedExclusions() {
        assertThrows(IllegalArgumentException.class, () -> PrefixDeclaration.block(
                "casing", "", " Casing", GTValues.U, "material/casing", "bad tag", List.of("Iron")));
        assertThrows(IllegalArgumentException.class, () -> new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot",
                List.of("Iron"), Set.of(), List.of("Copper", "Copper")));
    }

    @Test
    void rejectsMaterialNamesThatAreNotIdentifiers() {
        assertThrows(IllegalArgumentException.class, () -> new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot",
                List.of("Iron Ingot"), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot",
                List.of("gt:iron"), Set.of()));
    }

    @Test
    void rejectsInvalidExcludedMaterialNames() {
        assertThrows(IllegalArgumentException.class, () -> new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot",
                List.of("Iron"), Set.of(), List.of("bad name")));
    }

    @Test
    void builderValidatesUnitsAndFreezesMaterialKeys() {
        var builder = PrefixDeclaration.builder("plateExample")
                .display("", " Plate").amount(GTValues.U).texture("example/plate").material("Iron");
        var prefix = builder.build();
        builder.material("Gold");
        assertEquals(List.of(new gregtech.api.material.MaterialKey("Iron")), prefix.materials());
        assertEquals("plateExample", prefix.key().name());
        assertThrows(IllegalArgumentException.class, () -> builder.amount(1).build());
    }
}
