package gregtech.api.addon.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MaterialDeclarationTest {
    @Test
    void missingKeyAndByproductHaveContext() {
        assertEquals(
                "key",
                assertThrows(
                                NullPointerException.class,
                                () -> new MaterialDeclaration(
                                        null, "Test", 0, 300, 1000, 1, "", Set.of(), List.of()))
                        .getMessage());
        var error = assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("Test"),
                        "Test",
                        0,
                        300,
                        1000,
                        1,
                        "",
                        Set.of(MaterialDeclaration.Feature.ORES),
                        Collections.singletonList(null)));
        assertTrue(error.getMessage().contains("Test") && error.getMessage().contains("oreByproducts"));
    }

    @Test
    void invalidByproductsDoNotEnableOresOrReplaceValidValues() {
        var builder = MaterialDeclaration.builder("Test");
        assertThrows(IllegalArgumentException.class, () -> builder.oreByproducts("Iron", null));
        assertFalse(builder.build().has(MaterialDeclaration.Feature.ORES));
        builder.oreByproducts("Gold");
        assertThrows(IllegalArgumentException.class, () -> builder.oreByproducts("Bad Id"));
        assertEquals(List.of(new MaterialKey("Gold")), builder.build().oreByproducts());
    }

    @Test
    void featuresValidateEmptyMutuallyExclusiveAndRequiredFields() {
        MaterialDeclaration declared = MaterialDeclaration.builder("TestMaterial")
                .dust()
                .metal()
                .oreByproducts("Iron", "Nickel")
                .build();
        assertTrue(declared.has(MaterialDeclaration.Feature.DUST));
        assertTrue(declared.features().contains(MaterialDeclaration.Feature.ORES));
        assertTrue(MaterialDeclaration.builder("TestMaterial").build().features().isEmpty());

        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, null, Set.of(), List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, "", Set.of(), null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, "", null, List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("TestMaterial"),
                        "Test",
                        0xFFFFFF,
                        0,
                        0,
                        1,
                        "",
                        Set.of(),
                        List.of(new MaterialKey("Iron"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> MaterialDeclaration.builder("TestMaterial").gas().liquid().build());
        assertThrows(
                IllegalArgumentException.class,
                () -> new MaterialDeclaration(
                        new MaterialKey("TestMaterial"),
                        "Test",
                        0xFFFFFF,
                        0,
                        0,
                        1,
                        "",
                        Set.of(MaterialDeclaration.Feature.GAS, MaterialDeclaration.Feature.LIQUID),
                        List.of()));
    }

    @Test
    void smeltingTargetValidatesUnitFractionsAndSourceMaterial() {
        assertEquals(GTValues.U4, new SmeltingTargetDeclaration("Iron", "Steel", GTValues.U4).amount());
        assertThrows(
                IllegalArgumentException.class, () -> new SmeltingTargetDeclaration("Iron", "Steel", 1));
        assertThrows(
                IllegalArgumentException.class,
                () -> new SmeltingTargetDeclaration(null, "Steel", GTValues.U));
    }
}
