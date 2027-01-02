package gregtech.api.addon.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PrefixDeclarationTest {
    @Test
    void acceptsIdentifierMaterialNames() {
        PrefixDeclaration prefix = new PrefixDeclaration(
                "ingot",
                "",
                " Ingot",
                GTValues.U,
                "material/ingot",
                List.of("Iron", "CertusQuartz"),
                Set.of());
        assertEquals(
                List.of("Iron", "CertusQuartz"),
                prefix.materials().stream().map(MaterialKey::name).toList());
    }

    @Test
    void acceptsFractionalUnitsDownToU72AndRejectsSubUnitAmounts() {
        PrefixDeclaration tiny = new PrefixDeclaration(
                "dustTinyAddon", "Tiny ", " Dust", GTValues.U9, "dust_tiny", List.of("Iron"), Set.of());
        assertEquals(GTValues.U9, tiny.amount());
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "dustTinyAddon",
                        "Tiny ",
                        " Dust",
                        GTValues.U72 - 1,
                        "dust_tiny",
                        List.of("Iron"),
                        Set.of()));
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
    void rejectsNullDisplayConditionsAndExcludedLists() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot", null, " Ingot", GTValues.U, "material/ingot", List.of("Iron"), Set.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("Iron"), null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("Iron"), Set.of(), null));
    }

    @Test
    void rejectsInvalidBlockTagAndRepeatedExclusions() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PrefixDeclaration.block(
                        "casing", "", " Casing", GTValues.U, "material/casing", "bad tag", List.of("Iron")));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot",
                        "",
                        " Ingot",
                        GTValues.U,
                        "material/ingot",
                        List.of("Iron"),
                        Set.of(),
                        List.of("Copper", "Copper")));
    }

    @Test
    void rejectsMaterialNamesThatAreNotIdentifiers() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("Iron Ingot"), Set.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("gt:iron"), Set.of()));
    }

    @Test
    void rejectsInvalidExcludedMaterialNames() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        "ingot",
                        "",
                        " Ingot",
                        GTValues.U,
                        "material/ingot",
                        List.of("Iron"),
                        Set.of(),
                        List.of("bad name")));
    }

    @Test
    void builderValidatesUnitsAndFreezesMaterialKeys() {
        var builder = PrefixDeclaration.builder("plateExample")
                .display("", " Plate")
                .amount(GTValues.U)
                .texture("example/plate")
                .material("Iron");
        var prefix = builder.build();
        builder.material("Gold");
        assertEquals(List.of(new MaterialKey("Iron")), prefix.materials());
        assertEquals("plateExample", prefix.key().name());
        assertThrows(IllegalArgumentException.class, () -> builder.amount(1).build());
    }

    @Test
    void reportsMissingKeysAndListEntries() {
        var iron = new MaterialKey("Iron");
        assertEquals(
                "key",
                assertThrows(
                                NullPointerException.class,
                                () -> new PrefixDeclaration(
                                        null, "", " Dust", GTValues.U, "dust", List.of(iron), Set.of(), List.of(), false, ""))
                        .getMessage());
        var missing = Collections.<MaterialKey>singletonList(null);
        var error = assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        new FormKey("dust"), "", " Dust", GTValues.U, "dust", missing, Set.of(), List.of(), false, ""));
        assertTrue(error.getMessage().contains("dust") && error.getMessage().contains("materials"));
        error = assertThrows(
                IllegalArgumentException.class,
                () -> new PrefixDeclaration(
                        new FormKey("dust"), "", " Dust", GTValues.U, "dust", List.of(iron), Set.of(), missing, false, ""));
        assertTrue(error.getMessage().contains("dust") && error.getMessage().contains("excludedMaterials"));
    }

    @Test
    void failedBuilderCallsDoNotChangeThePrefix() {
        var builder = PrefixDeclaration.builder("sheet")
                .display("", " Sheet")
                .texture("sheet")
                .amount(GTValues.U)
                .material("Iron");
        assertThrows(NullPointerException.class, () -> builder.material((MaterialKey) null));
        assertThrows(NullPointerException.class, () -> builder.exclude((MaterialKey) null));
        assertThrows(NullPointerException.class, () -> builder.condition(null));
        assertThrows(NullPointerException.class, () -> builder.display("Bad", null));
        assertThrows(NullPointerException.class, () -> builder.block(null));
        var prefix = builder.exclude("Copper").build();
        assertEquals("", prefix.displayPrefix());
        assertEquals(List.of(new MaterialKey("Copper")), prefix.excludedMaterials());
    }
}
